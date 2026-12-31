"use client";

import * as React from "react";
import {
  CheckCircle2,
  FileText,
  Landmark,
  Plus,
  Printer,
  RotateCcw,
  Save,
  Sliders,
  Star,
} from "lucide-react";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  openChequePreviewPdf,
  useCreateChequeTemplateMutation,
  useGetChequeTemplatesQuery,
  useSetDefaultChequeTemplateMutation,
  useUpdateChequeTemplateMutation,
  type ChequeDateFormat,
  type ChequePrintTemplate,
  type SaveChequeTemplateRequest,
} from "@/services/cheque-print.service";
import { amountToWords } from "@/lib/sales-format";
import { formatMoney } from "@/lib/format";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Checkbox } from "@/components/ui/checkbox";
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
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";

export default function ChequePrintingStudioPage() {
  const { data: templates = [], isLoading, isFetching, refetch } = useGetChequeTemplatesQuery();
  const [createTemplate, { isLoading: isCreating }] = useCreateChequeTemplateMutation();
  const [updateTemplate, { isLoading: isUpdating }] = useUpdateChequeTemplateMutation();
  const [setDefaultTemplate, { isLoading: isSettingDefault }] = useSetDefaultChequeTemplateMutation();

  const [selectedId, setSelectedId] = React.useState<number | null>(null);
  const [form, setForm] = React.useState<SaveChequeTemplateRequest | null>(null);

  // Sample data for preview calibration
  const [samplePayee, setSamplePayee] = React.useState("Himalayan Trading Suppliers Pvt Ltd");
  const [sampleAmount, setSampleAmount] = React.useState("125450.50");
  const [sampleDate, setSampleDate] = React.useState("2026-09-15");
  const [sampleAcPayee, setSampleAcPayee] = React.useState(true);
  const [isPrintingPreview, setIsPrintingPreview] = React.useState(false);

  // Clone / New Template Dialog
  const [newDialogOpen, setNewDialogOpen] = React.useState(false);
  const [newBankName, setNewBankName] = React.useState("");
  const [newTemplateName, setNewTemplateName] = React.useState("");

  React.useEffect(() => {
    if (templates.length === 0) return;
    const match =
      (selectedId ? templates.find((t) => t.id === selectedId) : undefined) ??
      templates.find((t) => t.isDefault) ??
      templates[0];
    if (match) {
      setSelectedId(match.id);
      setForm(toForm(match));
    }
  }, [templates, selectedId]);

  const activeTemplate = React.useMemo(
    () => templates.find((t) => t.id === selectedId) ?? null,
    [templates, selectedId]
  );

  const handleSelectTemplate = (idStr: string) => {
    const num = Number(idStr);
    const tpl = templates.find((t) => t.id === num);
    if (tpl) {
      setSelectedId(tpl.id);
      setForm(toForm(tpl));
    }
  };

  const updateNumField = (key: keyof SaveChequeTemplateRequest, value: string) => {
    const parsed = Number(value);
    if (!Number.isFinite(parsed)) return;
    setForm((prev) => (prev ? { ...prev, [key]: parsed } : prev));
  };

  const handleSaveTemplate = async () => {
    if (!activeTemplate || !form) return;
    try {
      await updateTemplate({ id: activeTemplate.id, data: form }).unwrap();
      toast.success(`Saved calibration for ${form.templateName}`);
    } catch (err) {
      toast.error("Failed to save template", { description: getApiErrorMessage(err) });
    }
  };

  const handleSetDefault = async () => {
    if (!activeTemplate) return;
    try {
      await setDefaultTemplate(activeTemplate.id).unwrap();
      toast.success(`${activeTemplate.templateName} set as company default`);
    } catch (err) {
      toast.error("Failed to set default template", { description: getApiErrorMessage(err) });
    }
  };

  const handleCreateCustomTemplate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!form || !newBankName.trim() || !newTemplateName.trim()) {
      toast.error("Bank name and template name are required.");
      return;
    }
    try {
      const created = await createTemplate({
        ...form,
        bankName: newBankName.trim(),
        templateName: newTemplateName.trim(),
        isDefault: false,
        isActive: true,
      }).unwrap();
      toast.success(`Created template ${created.templateName}`);
      setSelectedId(created.id);
      setForm(toForm(created));
      setNewDialogOpen(false);
      setNewBankName("");
      setNewTemplateName("");
    } catch (err) {
      toast.error("Failed to create template", { description: getApiErrorMessage(err) });
    }
  };

  const handlePrintPreviewPdf = async () => {
    if (!activeTemplate) return;
    try {
      setIsPrintingPreview(true);
      await openChequePreviewPdf({
        templateId: activeTemplate.id,
        payee: samplePayee,
        amount: Number(sampleAmount) > 0 ? Number(sampleAmount) : 125450.5,
        date: sampleDate,
        acPayee: sampleAcPayee,
      });
    } catch (err) {
      toast.error("Failed to open preview PDF", { description: getApiErrorMessage(err) });
    } finally {
      setIsPrintingPreview(false);
    }
  };

  const parsedAmount = Number(sampleAmount) > 0 ? Number(sampleAmount) : 0;
  const words = amountToWords(parsedAmount, "");
  const [line1Words, line2Words] = splitWordsPreview(words);

  // Preview scale: 3.4 px per mm -> ~690 x 313 px for 203x92mm cheque
  const pxPerMm = 3.4;

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4">
        <div>
          <div className="flex items-center gap-2">
            <FileText className="h-7 w-7 text-primary" />
            <h1 className="text-2xl font-bold tracking-tight">
              Cheque Printing &amp; Calibration Studio (चेक छपाइ)
            </h1>
          </div>
          <p className="text-sm text-muted-foreground mt-1">
            Configure exact millimeter coordinates for Nepali bank CTS-2010 cheque leaves and preview South Asian Lakh/Crore cheque layouts before printing.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button variant="outline" size="sm" onClick={() => refetch()} disabled={isFetching}>
            <RotateCcw className={`h-4 w-4 mr-1.5 ${isFetching ? "animate-spin" : ""}`} />
            Refresh
          </Button>
          <Button
            variant="outline"
            size="sm"
            onClick={() => {
              setNewBankName(form?.bankName ? `${form.bankName} Custom` : "");
              setNewTemplateName("");
              setNewDialogOpen(true);
            }}
            disabled={!form}
          >
            <Plus className="h-4 w-4 mr-1.5" />
            Clone / New Template
          </Button>
          <Button
            size="sm"
            variant="secondary"
            onClick={handlePrintPreviewPdf}
            disabled={!activeTemplate || isPrintingPreview}
          >
            <Printer className="h-4 w-4 mr-1.5" />
            {isPrintingPreview ? "Rendering PDF..." : "Print Test Calibration PDF"}
          </Button>
        </div>
      </div>

      {/* Template Picker & Sample Controls */}
      <Card>
        <CardContent className="pt-5 pb-5 grid grid-cols-1 md:grid-cols-6 gap-4 items-end">
          <div className="md:col-span-2">
            <Label className="text-xs font-semibold uppercase text-muted-foreground mb-1.5 block">
              Bank Cheque Template
            </Label>
            <Select
              value={selectedId ? String(selectedId) : ""}
              onValueChange={handleSelectTemplate}
              disabled={isLoading || templates.length === 0}
            >
              <SelectTrigger>
                <SelectValue placeholder={isLoading ? "Loading templates..." : "Select bank template"} />
              </SelectTrigger>
              <SelectContent>
                {templates.map((t) => (
                  <SelectItem key={t.id} value={String(t.id)}>
                    {t.bankName} — {t.templateName} {t.isDefault ? "(Default)" : ""}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>

          <div>
            <Label className="text-xs font-semibold uppercase text-muted-foreground mb-1.5 block">
              Test Payee Name
            </Label>
            <Input value={samplePayee} onChange={(e) => setSamplePayee(e.target.value)} />
          </div>

          <div>
            <Label className="text-xs font-semibold uppercase text-muted-foreground mb-1.5 block">
              Test Amount (NPR)
            </Label>
            <Input
              type="number"
              step="0.01"
              value={sampleAmount}
              onChange={(e) => setSampleAmount(e.target.value)}
            />
          </div>

          <div>
            <Label className="text-xs font-semibold uppercase text-muted-foreground mb-1.5 block">
              Test Cheque Date
            </Label>
            <Input
              type="date"
              value={sampleDate}
              onChange={(e) => setSampleDate(e.target.value)}
            />
          </div>

          <div className="flex items-center justify-between gap-2 pb-1">
            <label className="flex items-center gap-2 text-xs font-medium cursor-pointer select-none">
              <Checkbox
                checked={sampleAcPayee}
                onCheckedChange={(v) => setSampleAcPayee(Boolean(v))}
              />
              <span>A/C Payee Only</span>
            </label>
            {activeTemplate && !activeTemplate.isDefault && (
              <Button
                size="sm"
                variant="outline"
                onClick={handleSetDefault}
                disabled={isSettingDefault}
              >
                <Star className="h-3.5 w-3.5 mr-1" />
                Set Default
              </Button>
            )}
            {activeTemplate?.isDefault && (
              <Badge className="bg-emerald-600 text-white gap-1">
                <CheckCircle2 className="h-3 w-3" /> Default
              </Badge>
            )}
          </div>
        </CardContent>
      </Card>

      {form && (
        <div className="grid grid-cols-1 xl:grid-cols-12 gap-6">
          {/* Live Scaled Cheque Preview */}
          <Card className="xl:col-span-7">
            <CardHeader>
              <CardTitle className="text-base flex items-center gap-2">
                <Landmark className="h-4 w-4 text-primary" />
                Live Scaled Preview ({form.pageWidthMm}mm &times; {form.pageHeightMm}mm)
              </CardTitle>
              <CardDescription>
                Save calibration changes before running &ldquo;Print Test Calibration PDF&rdquo; so the OpenPDF engine uses updated millimeter coordinates.
              </CardDescription>
            </CardHeader>
            <CardContent className="overflow-x-auto">
              <div
                className="relative border-2 border-slate-400 rounded-md shadow-inner bg-gradient-to-br from-slate-50 via-blue-50/40 to-amber-50/30 select-none overflow-hidden"
                style={{
                  width: `${Math.round(form.pageWidthMm * pxPerMm)}px`,
                  height: `${Math.round(form.pageHeightMm * pxPerMm)}px`,
                }}
              >
                {/* Faint CTS-2010 guide header */}
                <div className="absolute top-2 left-4 text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                  {form.bankName} — Preview Leaf
                </div>

                {/* A/C Payee Only Stamp */}
                {sampleAcPayee && (
                  <div
                    className="absolute border-y border-slate-800 px-1.5 py-0.5 text-[9px] font-bold tracking-wider text-slate-900 -rotate-[22deg]"
                    style={{
                      left: `${form.acPayeeXMm * pxPerMm}px`,
                      top: `${form.acPayeeYMm * pxPerMm}px`,
                    }}
                  >
                    A/C PAYEE ONLY
                  </div>
                )}

                {/* Date */}
                <div
                  className="absolute font-mono text-xs font-bold tracking-[0.22em] text-slate-900 border border-dashed border-blue-300/70 px-1 bg-white/60"
                  style={{
                    left: `${form.dateXMm * pxPerMm}px`,
                    top: `${form.dateYMm * pxPerMm}px`,
                  }}
                >
                  {formatPreviewDate(sampleDate, form.dateFormat)}
                </div>

                {/* Payee */}
                <div
                  className="absolute text-xs font-bold text-slate-900 border-b border-dotted border-slate-400 truncate bg-white/50 px-1"
                  style={{
                    left: `${form.payeeXMm * pxPerMm}px`,
                    top: `${form.payeeYMm * pxPerMm}px`,
                    width: `${form.payeeWidthMm * pxPerMm}px`,
                  }}
                >
                  ** {samplePayee} **
                </div>

                {/* Amount in Words Line 1 */}
                <div
                  className="absolute text-[11px] font-medium text-slate-800 border-b border-dotted border-slate-400 truncate bg-white/50 px-1"
                  style={{
                    left: `${form.amountWordsLine1XMm * pxPerMm}px`,
                    top: `${form.amountWordsLine1YMm * pxPerMm}px`,
                    width: `${form.amountWordsLine1WidthMm * pxPerMm}px`,
                  }}
                >
                  ** {line1Words}
                </div>

                {/* Amount in Words Line 2 */}
                {line2Words && (
                  <div
                    className="absolute text-[11px] font-medium text-slate-800 border-b border-dotted border-slate-400 bg-white/50 px-1"
                    style={{
                      left: `${form.amountWordsLine2XMm * pxPerMm}px`,
                      top: `${form.amountWordsLine2YMm * pxPerMm}px`,
                    }}
                  >
                    {line2Words} **
                  </div>
                )}

                {/* Amount in Figures */}
                <div
                  className="absolute font-mono text-xs font-bold text-slate-900 border border-dashed border-emerald-400 bg-white/70 px-1.5 py-0.5"
                  style={{
                    left: `${form.amountFiguresXMm * pxPerMm}px`,
                    top: `${form.amountFiguresYMm * pxPerMm}px`,
                  }}
                >
                  ** {formatMoney(parsedAmount)}/- **
                </div>
              </div>
            </CardContent>
          </Card>

          {/* Coordinate Calibration Controls */}
          <Card className="xl:col-span-5">
            <CardHeader className="flex flex-row items-center justify-between">
              <div>
                <CardTitle className="text-base flex items-center gap-2">
                  <Sliders className="h-4 w-4 text-primary" />
                  Millimeter Coordinates (mm)
                </CardTitle>
                <CardDescription>Origin (0, 0) is top-left of the cheque leaf.</CardDescription>
              </div>
              <Button size="sm" onClick={handleSaveTemplate} disabled={isUpdating}>
                <Save className="h-4 w-4 mr-1.5" />
                {isUpdating ? "Saving..." : "Save Template"}
              </Button>
            </CardHeader>
            <CardContent className="space-y-4">
              <div className="grid grid-cols-3 gap-3">
                <div>
                  <Label className="text-xs">Page Width (mm)</Label>
                  <Input
                    type="number"
                    step="0.5"
                    value={form.pageWidthMm}
                    onChange={(e) => updateNumField("pageWidthMm", e.target.value)}
                  />
                </div>
                <div>
                  <Label className="text-xs">Page Height (mm)</Label>
                  <Input
                    type="number"
                    step="0.5"
                    value={form.pageHeightMm}
                    onChange={(e) => updateNumField("pageHeightMm", e.target.value)}
                  />
                </div>
                <div>
                  <Label className="text-xs">Date Format</Label>
                  <Select
                    value={form.dateFormat}
                    onValueChange={(v) =>
                      setForm((prev) => (prev ? { ...prev, dateFormat: v as ChequeDateFormat } : prev))
                    }
                  >
                    <SelectTrigger>
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="DDMMYYYY">DDMMYYYY (Boxes)</SelectItem>
                      <SelectItem value="BS">Nepali BS</SelectItem>
                      <SelectItem value="AD">AD (dd/MM/yyyy)</SelectItem>
                      <SelectItem value="DUAL">Dual BS + AD</SelectItem>
                    </SelectContent>
                  </Select>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3 border-t pt-3">
                <CoordInput label="Date X (mm)" value={form.dateXMm} onChange={(v) => updateNumField("dateXMm", v)} />
                <CoordInput label="Date Y (mm)" value={form.dateYMm} onChange={(v) => updateNumField("dateYMm", v)} />
                <CoordInput label="Payee X (mm)" value={form.payeeXMm} onChange={(v) => updateNumField("payeeXMm", v)} />
                <CoordInput label="Payee Y (mm)" value={form.payeeYMm} onChange={(v) => updateNumField("payeeYMm", v)} />
                <CoordInput label="Payee Width (mm)" value={form.payeeWidthMm} onChange={(v) => updateNumField("payeeWidthMm", v)} />
                <CoordInput label="Figures X (mm)" value={form.amountFiguresXMm} onChange={(v) => updateNumField("amountFiguresXMm", v)} />
                <CoordInput label="Figures Y (mm)" value={form.amountFiguresYMm} onChange={(v) => updateNumField("amountFiguresYMm", v)} />
                <CoordInput label="Words L1 Width (mm)" value={form.amountWordsLine1WidthMm} onChange={(v) => updateNumField("amountWordsLine1WidthMm", v)} />
                <CoordInput label="Words L1 X (mm)" value={form.amountWordsLine1XMm} onChange={(v) => updateNumField("amountWordsLine1XMm", v)} />
                <CoordInput label="Words L1 Y (mm)" value={form.amountWordsLine1YMm} onChange={(v) => updateNumField("amountWordsLine1YMm", v)} />
                <CoordInput label="Words L2 X (mm)" value={form.amountWordsLine2XMm} onChange={(v) => updateNumField("amountWordsLine2XMm", v)} />
                <CoordInput label="Words L2 Y (mm)" value={form.amountWordsLine2YMm} onChange={(v) => updateNumField("amountWordsLine2YMm", v)} />
                <CoordInput label="A/C Payee X (mm)" value={form.acPayeeXMm} onChange={(v) => updateNumField("acPayeeXMm", v)} />
                <CoordInput label="A/C Payee Y (mm)" value={form.acPayeeYMm} onChange={(v) => updateNumField("acPayeeYMm", v)} />
              </div>
            </CardContent>
          </Card>
        </div>
      )}

      {/* Clone / New Template Modal */}
      <Dialog open={newDialogOpen} onOpenChange={setNewDialogOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Create Custom Cheque Template</DialogTitle>
            <DialogDescription>
              Clones the current millimeter coordinates into a new editable bank template.
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={handleCreateCustomTemplate} className="space-y-4">
            <div>
              <Label className="text-xs">Bank Name *</Label>
              <Input
                value={newBankName}
                onChange={(e) => setNewBankName(e.target.value)}
                placeholder="e.g. Sanima Bank"
                required
              />
            </div>
            <div>
              <Label className="text-xs">Template Name *</Label>
              <Input
                value={newTemplateName}
                onChange={(e) => setNewTemplateName(e.target.value)}
                placeholder="e.g. Sanima Bank Standard (CTS-2010)"
                required
              />
            </div>
            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setNewDialogOpen(false)}>
                Cancel
              </Button>
              <Button type="submit" disabled={isCreating}>
                {isCreating ? "Creating..." : "Create Template"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}

function CoordInput({
  label,
  value,
  onChange,
}: {
  label: string;
  value: number;
  onChange: (val: string) => void;
}) {
  return (
    <div>
      <Label className="text-xs">{label}</Label>
      <Input type="number" step="0.5" value={value} onChange={(e) => onChange(e.target.value)} />
    </div>
  );
}

function toForm(t: ChequePrintTemplate): SaveChequeTemplateRequest {
  return {
    bankName: t.bankName,
    templateName: t.templateName,
    pageWidthMm: t.pageWidthMm,
    pageHeightMm: t.pageHeightMm,
    dateFormat: t.dateFormat,
    dateXMm: t.dateXMm,
    dateYMm: t.dateYMm,
    payeeXMm: t.payeeXMm,
    payeeYMm: t.payeeYMm,
    payeeWidthMm: t.payeeWidthMm,
    amountWordsLine1XMm: t.amountWordsLine1XMm,
    amountWordsLine1YMm: t.amountWordsLine1YMm,
    amountWordsLine1WidthMm: t.amountWordsLine1WidthMm,
    amountWordsLine2XMm: t.amountWordsLine2XMm,
    amountWordsLine2YMm: t.amountWordsLine2YMm,
    amountFiguresXMm: t.amountFiguresXMm,
    amountFiguresYMm: t.amountFiguresYMm,
    acPayeeXMm: t.acPayeeXMm,
    acPayeeYMm: t.acPayeeYMm,
    isDefault: t.isDefault,
    isActive: t.isActive,
  };
}

function splitWordsPreview(words: string): [string, string] {
  const clean = words.trim();
  if (clean.length <= 54) return [clean, ""];
  const cut = clean.lastIndexOf(" ", 54);
  if (cut <= 0) return [clean, ""];
  return [clean.slice(0, cut), clean.slice(cut + 1)];
}

function formatPreviewDate(dateStr: string, fmt: ChequeDateFormat): string {
  const parts = dateStr.split("-");
  if (parts.length !== 3) return dateStr;
  const [y, m, d] = parts;
  if (fmt === "DDMMYYYY") return `${d}${m}${y}`;
  if (fmt === "AD") return `${d}/${m}/${y}`;
  return dateStr;
}
