"use client";
/* eslint-disable @next/next/no-img-element -- Client-side stamp/signature preview & data URLs require native <img> */

import * as React from "react";
import {
  Eraser,
  ImagePlus,
  Loader2,
  Lock,
  PenTool,
  Save,
  ShieldAlert,
  Stamp,
  Trash2,
} from "lucide-react";
import { toast } from "sonner";
import {
  companyInvoiceSettingsService,
  type CompanyInvoiceSettings,
  type StampSignatureSize,
} from "@/services/company-invoice-settings.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { PrintSignatureBlock } from "@/components/print/print-signature-block";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { cn } from "@/lib/utils";

interface CompanyStampSignatureSettingsProps {
  companyId: number;
  companyName: string;
  isAdmin: boolean;
  initialSettings?: CompanyInvoiceSettings | null;
  onSettingsUpdated?: (updated: CompanyInvoiceSettings) => void;
}

const SIZE_OPTIONS: { value: StampSignatureSize; label: string; hint: string }[] = [
  { value: "SMALL", label: "Small", hint: "36 px height" },
  { value: "MEDIUM", label: "Medium", hint: "56 px height" },
  { value: "LARGE", label: "Large", hint: "80 px height" },
];

const MAX_ENCODED_DATA_URL_BYTES = 500 * 1024;

function estimateBase64Bytes(dataUrl: string): number {
  const commaIdx = dataUrl.indexOf(",");
  if (commaIdx === -1) return 0;
  const b64 = dataUrl.slice(commaIdx + 1);
  return Math.floor((b64.length * 3) / 4);
}

/**
 * Processes an uploaded image file onto an offscreen canvas, optionally removing
 * near-white background pixels above `threshold` so dark ink stands out cleanly.
 */
function processUploadedImageFile(
  file: File,
  removeWhiteBg: boolean,
  threshold: number,
): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error("Could not read selected file."));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error("Unsupported or corrupted image file."));
      img.onload = () => {
        const maxWidth = 600;
        const maxHeight = 320;
        let width = img.naturalWidth || img.width;
        let height = img.naturalHeight || img.height;
        const scale = Math.min(1, maxWidth / width, maxHeight / height);
        width = Math.max(1, Math.round(width * scale));
        height = Math.max(1, Math.round(height * scale));

        const canvas = document.createElement("canvas");
        canvas.width = width;
        canvas.height = height;
        const ctx = canvas.getContext("2d");
        if (!ctx) {
          reject(new Error("Canvas rendering context unavailable."));
          return;
        }
        ctx.drawImage(img, 0, 0, width, height);

        if (removeWhiteBg) {
          const imageData = ctx.getImageData(0, 0, width, height);
          const pixels = imageData.data;
          const minChannelFloor = Math.max(0, threshold - 25);
          for (let i = 0; i < pixels.length; i += 4) {
            const r = pixels[i] ?? 0;
            const g = pixels[i + 1] ?? 0;
            const b = pixels[i + 2] ?? 0;
            const lum = (r + g + b) / 3;
            const minChannel = Math.min(r, g, b);
            if (lum >= threshold && minChannel >= minChannelFloor) {
              pixels[i + 3] = 0;
            }
          }
          ctx.putImageData(imageData, 0, 0);
        }

        const pngUrl = canvas.toDataURL("image/png");
        if (estimateBase64Bytes(pngUrl) > MAX_ENCODED_DATA_URL_BYTES) {
          reject(new Error("Processed PNG exceeds 500 KB limit. Try a smaller or cropped image."));
          return;
        }
        resolve(pngUrl);
      };
      img.src = String(reader.result);
    };
    reader.readAsDataURL(file);
  });
}

interface SignaturePadProps {
  disabled?: boolean;
  onCapture: (dataUrl: string) => void;
}

function SignatureCanvasPad({ disabled, onCapture }: SignaturePadProps) {
  const canvasRef = React.useRef<HTMLCanvasElement | null>(null);
  const drawingRef = React.useRef(false);
  const hasStrokeRef = React.useRef(false);
  const [inkColor, setInkColor] = React.useState<"#0F172A" | "#1E3A8A">("#0F172A");

  const getCoords = (e: React.PointerEvent<HTMLCanvasElement>) => {
    const canvas = canvasRef.current;
    if (!canvas) return { x: 0, y: 0 };
    const rect = canvas.getBoundingClientRect();
    return {
      x: ((e.clientX - rect.left) / rect.width) * canvas.width,
      y: ((e.clientY - rect.top) / rect.height) * canvas.height,
    };
  };

  const handlePointerDown = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (disabled) return;
    const canvas = canvasRef.current;
    const ctx = canvas?.getContext("2d");
    if (!canvas || !ctx) return;
    canvas.setPointerCapture(e.pointerId);
    const { x, y } = getCoords(e);
    ctx.strokeStyle = inkColor;
    ctx.lineWidth = 2.6;
    ctx.lineCap = "round";
    ctx.lineJoin = "round";
    ctx.beginPath();
    ctx.moveTo(x, y);
    drawingRef.current = true;
    hasStrokeRef.current = true;
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (!drawingRef.current || disabled) return;
    const ctx = canvasRef.current?.getContext("2d");
    if (!ctx) return;
    const { x, y } = getCoords(e);
    ctx.lineTo(x, y);
    ctx.stroke();
  };

  const finishStroke = () => {
    if (!drawingRef.current) return;
    drawingRef.current = false;
    const canvas = canvasRef.current;
    if (canvas && hasStrokeRef.current) {
      onCapture(canvas.toDataURL("image/png"));
    }
  };

  const handleClear = () => {
    const canvas = canvasRef.current;
    const ctx = canvas?.getContext("2d");
    if (!canvas || !ctx) return;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    hasStrokeRef.current = false;
  };

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
        <span className="text-muted-foreground">Sign inside the box below</span>
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            disabled={disabled}
            onClick={() => setInkColor("#0F172A")}
            className={cn(
              "h-6 rounded border px-2 text-[11px] font-medium",
              inkColor === "#0F172A"
                ? "border-primary bg-primary/10 text-primary"
                : "text-muted-foreground",
            )}
          >
            Black Ink
          </button>
          <button
            type="button"
            disabled={disabled}
            onClick={() => setInkColor("#1E3A8A")}
            className={cn(
              "h-6 rounded border px-2 text-[11px] font-medium",
              inkColor === "#1E3A8A"
                ? "border-primary bg-primary/10 text-primary"
                : "text-muted-foreground",
            )}
          >
            Blue Ink
          </button>
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={disabled}
            onClick={handleClear}
            className="h-6 px-2 text-[11px]"
          >
            <Eraser className="mr-1 h-3 w-3" />
            Clear
          </Button>
        </div>
      </div>
      <canvas
        ref={canvasRef}
        width={520}
        height={160}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={finishStroke}
        onPointerCancel={finishStroke}
        className={cn(
          "w-full h-36 rounded-lg border-2 border-dashed bg-white touch-none",
          disabled ? "cursor-not-allowed opacity-60" : "cursor-crosshair border-muted-foreground/40",
        )}
      />
    </div>
  );
}

interface AssetSlotProps {
  title: string;
  description: string;
  imageUrl: string | null;
  sourceFile: File | null;
  mode: "upload" | "draw";
  removeBg: boolean;
  threshold: number;
  disabled: boolean;
  allowDraw?: boolean;
  onModeChange: (mode: "upload" | "draw") => void;
  onRemoveBgChange: (val: boolean) => void;
  onThresholdChange: (val: number) => void;
  onFileSelected: (file: File | null) => void;
  onImageChange: (dataUrl: string | null) => void;
  onDeleteServerAsset: () => void;
}

function AssetSlotEditor({
  title,
  description,
  imageUrl,
  sourceFile,
  mode,
  removeBg,
  threshold,
  disabled,
  allowDraw = false,
  onModeChange,
  onRemoveBgChange,
  onThresholdChange,
  onFileSelected,
  onImageChange,
  onDeleteServerAsset,
}: AssetSlotProps) {
  const inputId = React.useId();

  const applyProcessing = React.useCallback(
    async (file: File, cleanBg: boolean, thresh: number) => {
      try {
        const pngUrl = await processUploadedImageFile(file, cleanBg, thresh);
        onImageChange(pngUrl);
      } catch (err) {
        toast.error(err instanceof Error ? err.message : "Failed to process image");
      }
    },
    [onImageChange],
  );

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0] ?? null;
    e.target.value = "";
    if (!file) return;
    if (!["image/png", "image/jpeg", "image/webp"].includes(file.type)) {
      toast.error("Please upload a PNG, JPEG, or WebP image.");
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      toast.error("Source image file must be 5 MB or less.");
      return;
    }
    onFileSelected(file);
    await applyProcessing(file, removeBg, threshold);
  };

  return (
    <div className="rounded-xl border bg-muted/15 p-4 space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <h3 className="text-sm font-semibold">{title}</h3>
          <p className="text-xs text-muted-foreground">{description}</p>
        </div>
        {imageUrl && (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            disabled={disabled}
            onClick={onDeleteServerAsset}
            className="h-8 text-xs text-destructive hover:text-destructive hover:bg-destructive/10"
          >
            <Trash2 className="mr-1 h-3.5 w-3.5" />
            Remove
          </Button>
        )}
      </div>

      {allowDraw && (
        <div className="inline-flex rounded-md border bg-background p-0.5 text-xs">
          <button
            type="button"
            disabled={disabled}
            onClick={() => onModeChange("upload")}
            className={cn(
              "inline-flex items-center gap-1 rounded px-2.5 py-1 font-medium transition-colors",
              mode === "upload" ? "bg-primary text-primary-foreground" : "text-muted-foreground",
            )}
          >
            <ImagePlus className="h-3.5 w-3.5" />
            Upload Photo
          </button>
          <button
            type="button"
            disabled={disabled}
            onClick={() => onModeChange("draw")}
            className={cn(
              "inline-flex items-center gap-1 rounded px-2.5 py-1 font-medium transition-colors",
              mode === "draw" ? "bg-primary text-primary-foreground" : "text-muted-foreground",
            )}
          >
            <PenTool className="h-3.5 w-3.5" />
            Sign on Screen
          </button>
        </div>
      )}

      {mode === "draw" && allowDraw ? (
        <SignatureCanvasPad
          disabled={disabled}
          onCapture={(url) => {
            onFileSelected(null);
            onImageChange(url);
          }}
        />
      ) : (
        <div className="space-y-3">
          <div className="flex flex-wrap items-center gap-2">
            <label
              htmlFor={inputId}
              className={cn(
                "inline-flex min-h-[40px] cursor-pointer items-center gap-2 rounded-md border bg-background px-3 py-1.5 text-xs font-medium shadow-2xs hover:bg-accent",
                disabled && "pointer-events-none opacity-50",
              )}
            >
              <ImagePlus className="h-4 w-4 text-primary" />
              <span>{sourceFile ? sourceFile.name : "Choose PNG / JPEG / WebP"}</span>
            </label>
            <input
              id={inputId}
              type="file"
              accept="image/png,image/jpeg,image/webp"
              disabled={disabled}
              onChange={handleFileChange}
              className="sr-only"
            />
          </div>

          <div className="flex flex-col gap-2 rounded-lg border bg-background/80 p-3 text-xs">
            <div className="flex items-center justify-between gap-2">
              <Label htmlFor={`${inputId}-bg`} className="text-xs font-medium cursor-pointer">
                White-background removal (keep dark ink)
              </Label>
              <Switch
                id={`${inputId}-bg`}
                checked={removeBg}
                disabled={disabled}
                onCheckedChange={(checked) => {
                  onRemoveBgChange(checked);
                  if (sourceFile) {
                    void applyProcessing(sourceFile, checked, threshold);
                  }
                }}
              />
            </div>
            {removeBg && (
              <div className="flex items-center gap-3 pt-1">
                <span className="text-[11px] text-muted-foreground shrink-0">
                  Threshold ({threshold})
                </span>
                <input
                  type="range"
                  min={130}
                  max={245}
                  step={5}
                  value={threshold}
                  disabled={disabled}
                  onChange={(e) => {
                    const nextVal = Number(e.target.value);
                    onThresholdChange(nextVal);
                    if (sourceFile) {
                      void applyProcessing(sourceFile, removeBg, nextVal);
                    }
                  }}
                  className="w-full accent-primary"
                />
              </div>
            )}
          </div>
        </div>
      )}

      {imageUrl && (
        <div className="rounded-lg border bg-white p-3 flex items-center justify-center min-h-20">
          <img
            src={imageUrl}
            alt={title}
            className="max-h-24 object-contain"
          />
        </div>
      )}
    </div>
  );
}

export function CompanyStampSignatureSettings({
  companyId,
  companyName,
  isAdmin,
  initialSettings = null,
  onSettingsUpdated,
}: CompanyStampSignatureSettingsProps) {
  const [loading, setLoading] = React.useState(!initialSettings && companyId > 0);
  const [saving, setSaving] = React.useState(false);

  const [stampImageUrl, setStampImageUrl] = React.useState<string | null>(
    initialSettings?.stampImageUrl ?? null,
  );
  const [signatureImageUrl, setSignatureImageUrl] = React.useState<string | null>(
    initialSettings?.signatureImageUrl ?? null,
  );
  const [size, setSize] = React.useState<StampSignatureSize>(
    initialSettings?.stampSignatureSize ?? "MEDIUM",
  );
  const [stampOnInvoices, setStampOnInvoices] = React.useState<boolean>(
    initialSettings?.stampOnInvoices ?? false,
  );
  const [stampOnReceipts, setStampOnReceipts] = React.useState<boolean>(
    initialSettings?.stampOnReceipts ?? false,
  );
  const [stampOnNotes, setStampOnNotes] = React.useState<boolean>(
    initialSettings?.stampOnNotes ?? false,
  );
  const [stampUpdatedAt, setStampUpdatedAt] = React.useState<string | null>(
    initialSettings?.stampUpdatedAt ?? null,
  );

  const [stampFile, setStampFile] = React.useState<File | null>(null);
  const [stampRemoveBg, setStampRemoveBg] = React.useState(true);
  const [stampThreshold, setStampThreshold] = React.useState(210);

  const [sigMode, setSigMode] = React.useState<"upload" | "draw">("draw");
  const [sigFile, setSigFile] = React.useState<File | null>(null);
  const [sigRemoveBg, setSigRemoveBg] = React.useState(true);
  const [sigThreshold, setSigThreshold] = React.useState(210);

  const applySettings = React.useCallback((s: CompanyInvoiceSettings) => {
    setStampImageUrl(s.stampImageUrl ?? null);
    setSignatureImageUrl(s.signatureImageUrl ?? null);
    setSize((s.stampSignatureSize as StampSignatureSize) ?? "MEDIUM");
    setStampOnInvoices(Boolean(s.stampOnInvoices));
    setStampOnReceipts(Boolean(s.stampOnReceipts));
    setStampOnNotes(Boolean(s.stampOnNotes));
    setStampUpdatedAt(s.stampUpdatedAt ?? null);
  }, []);

  React.useEffect(() => {
    if (initialSettings) {
      applySettings(initialSettings);
      setLoading(false);
      return;
    }
    if (!companyId || companyId <= 0) return;
    let cancelled = false;
    setLoading(true);
    companyInvoiceSettingsService
      .getSettings(companyId)
      .then((res) => {
        if (!cancelled && res) applySettings(res);
      })
      .catch((err) => {
        if (!cancelled) {
          toast.error("Could not load stamp & signature settings", {
            description: getApiErrorMessage(err),
          });
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [companyId, initialSettings, applySettings]);

  const handleSave = async () => {
    if (!isAdmin) return;
    setSaving(true);
    try {
      const updated = await companyInvoiceSettingsService.updateStampSignature(companyId, {
        stampImageUrl: stampImageUrl,
        signatureImageUrl: signatureImageUrl,
        clearStampImage: stampImageUrl === null,
        clearSignatureImage: signatureImageUrl === null,
        stampSignatureSize: size,
        stampOnInvoices,
        stampOnReceipts,
        stampOnNotes,
      });
      applySettings(updated);
      onSettingsUpdated?.(updated);
      toast.success("Stamp & signature settings saved");
    } catch (err) {
      toast.error("Failed to save stamp & signature", {
        description: getApiErrorMessage(err),
      });
    } finally {
      setSaving(false);
    }
  };

  const handleRemoveAsset = async (target: "STAMP" | "SIGNATURE") => {
    if (!isAdmin) return;
    if (target === "STAMP") {
      setStampImageUrl(null);
      setStampFile(null);
    } else {
      setSignatureImageUrl(null);
      setSigFile(null);
    }
    setSaving(true);
    try {
      const updated = await companyInvoiceSettingsService.deleteStampSignature(companyId, target);
      applySettings(updated);
      onSettingsUpdated?.(updated);
      toast.success(`${target === "STAMP" ? "Stamp" : "Signature"} removed`);
    } catch (err) {
      toast.error("Failed to remove asset", {
        description: getApiErrorMessage(err),
      });
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <Card>
        <CardContent className="flex items-center justify-center py-12">
          <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
        </CardContent>
      </Card>
    );
  }

  return (
    <Card>
      <CardHeader>
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-xl">
              <Stamp className="size-5 text-primary" />
              Stamp &amp; Authorized Signature
            </CardTitle>
            <CardDescription>
              Manage digital stamp and signatory assets for{" "}
              <span className="font-medium text-foreground">{companyName}</span>. Rendered strictly on issued bills &amp; receipts.
            </CardDescription>
          </div>
          <Badge variant="outline" className="text-[11px] font-medium">
            {stampUpdatedAt
              ? `Updated ${new Date(stampUpdatedAt).toLocaleDateString()}`
              : "Not configured"}
          </Badge>
        </div>
      </CardHeader>

      <CardContent className="space-y-6">
        {!isAdmin && (
          <div
            role="status"
            className="flex items-start gap-2.5 rounded-lg border border-amber-300 bg-amber-50 p-3 text-xs text-amber-900 dark:border-amber-800 dark:bg-amber-950/30 dark:text-amber-200"
          >
            <Lock className="size-4 shrink-0 mt-0.5" />
            <div>
              <strong>Admin-Only Control:</strong> Only company administrators (ADMIN, OWNER, TENANT_ADMIN, SUPER_ADMIN) can upload, modify, or remove stamp and signature images.
            </div>
          </div>
        )}

        <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
          <AssetSlotEditor
            title="Company Stamp / Seal"
            description="Upload a photo of your company rubber stamp (transparent PNG <= 500 KB)."
            imageUrl={stampImageUrl}
            sourceFile={stampFile}
            mode="upload"
            removeBg={stampRemoveBg}
            threshold={stampThreshold}
            disabled={!isAdmin || saving}
            onModeChange={() => undefined}
            onRemoveBgChange={setStampRemoveBg}
            onThresholdChange={setStampThreshold}
            onFileSelected={setStampFile}
            onImageChange={setStampImageUrl}
            onDeleteServerAsset={() => void handleRemoveAsset("STAMP")}
          />

          <AssetSlotEditor
            title="Authorized Signature"
            description="Upload a scanned signature or sign directly on screen."
            imageUrl={signatureImageUrl}
            sourceFile={sigFile}
            mode={sigMode}
            removeBg={sigRemoveBg}
            threshold={sigThreshold}
            disabled={!isAdmin || saving}
            allowDraw
            onModeChange={setSigMode}
            onRemoveBgChange={setSigRemoveBg}
            onThresholdChange={setSigThreshold}
            onFileSelected={setSigFile}
            onImageChange={setSignatureImageUrl}
            onDeleteServerAsset={() => void handleRemoveAsset("SIGNATURE")}
          />
        </div>

        {/* Size Selector */}
        <div className="space-y-2">
          <Label className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
            Print Size
          </Label>
          <div className="grid grid-cols-3 gap-2">
            {SIZE_OPTIONS.map((opt) => (
              <button
                key={opt.value}
                type="button"
                disabled={!isAdmin || saving}
                onClick={() => setSize(opt.value)}
                className={cn(
                  "rounded-lg border p-2.5 text-left transition-all min-h-[44px]",
                  size === opt.value
                    ? "border-primary bg-primary/5 ring-1 ring-primary"
                    : "hover:bg-muted/50",
                  (!isAdmin || saving) && "opacity-60 cursor-not-allowed",
                )}
              >
                <div className="text-xs font-semibold">{opt.label}</div>
                <div className="text-[11px] text-muted-foreground">{opt.hint}</div>
              </button>
            ))}
          </div>
        </div>

        {/* Placement Toggles */}
        <div className="space-y-2.5">
          <Label className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
            Where to Print (Issued Documents Only)
          </Label>
          <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-3">
            <div className="flex items-center justify-between gap-2 rounded-lg border p-3">
              <div>
                <p className="text-xs font-semibold">Invoices</p>
                <p className="text-[11px] text-muted-foreground">Issued Tax / Abbreviated bills</p>
              </div>
              <Switch
                checked={stampOnInvoices}
                disabled={!isAdmin || saving}
                onCheckedChange={setStampOnInvoices}
              />
            </div>

            <div className="flex items-center justify-between gap-2 rounded-lg border p-3">
              <div>
                <p className="text-xs font-semibold">Thermal Receipts</p>
                <p className="text-[11px] text-muted-foreground">POS sales receipts</p>
              </div>
              <Switch
                checked={stampOnReceipts}
                disabled={!isAdmin || saving}
                onCheckedChange={setStampOnReceipts}
              />
            </div>

            <div className="flex items-center justify-between gap-2 rounded-lg border p-3">
              <div>
                <p className="text-xs font-semibold">Credit / Debit Notes</p>
                <p className="text-[11px] text-muted-foreground">Posted return notes</p>
              </div>
              <Switch
                checked={stampOnNotes}
                disabled={!isAdmin || saving}
                onCheckedChange={setStampOnNotes}
              />
            </div>
          </div>
        </div>

        {/* Live Signature Block Preview */}
        <div className="space-y-2">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <Label className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
              Issued Bill Signature Preview
            </Label>
            <span className="inline-flex items-center gap-1 text-[11px] text-muted-foreground">
              <ShieldAlert className="size-3.5 text-amber-600" />
              Hidden automatically on Draft, Cancelled, and Financial Statement printouts
            </span>
          </div>
          <div className="rounded-lg border bg-white p-4 text-black">
            <PrintSignatureBlock
              signatories={[
                { label: "Customer / Received By", nepaliLabel: "बुझिलिनेको दस्तखत" },
                { label: "For Seller / Authorized Signature", nepaliLabel: "फाँटवाला / अख्तियार प्राप्त दस्तखत" },
              ]}
              stampImageUrl={stampImageUrl}
              signatureImageUrl={signatureImageUrl}
              stampSignatureSize={size}
              showStampAndSignature={Boolean(stampImageUrl || signatureImageUrl)}
            />
          </div>
        </div>

        {isAdmin && (
          <div className="flex justify-end pt-2">
            <Button
              type="button"
              disabled={saving}
              onClick={() => void handleSave()}
              className="min-h-[44px] sm:min-h-0"
            >
              {saving ? (
                <>
                  <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                  Saving…
                </>
              ) : (
                <>
                  <Save className="mr-2 h-4 w-4" />
                  Save Stamp &amp; Signature
                </>
              )}
            </Button>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
