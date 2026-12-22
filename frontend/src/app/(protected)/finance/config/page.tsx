"use client";

import * as React from "react";
import {
  Save,
  Zap,
  Landmark,
  ShoppingCart,
  Package,
} from "lucide-react";
import {
  useGetFinanceConfigQuery,
  useUpdateFinanceConfigMutation,
  useGetAccountsQuery,
  type UpdateFinanceConfigRequest,
} from "@/services/finance.service";
import { ListPageHeader } from "@/components/common/list-page-header";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { Card, CardContent, CardHeader, CardTitle, CardDescription } from "@/components/ui/card";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";

export default function FinanceConfigPage() {
  const { data: config } = useGetFinanceConfigQuery();
  const { data: accounts } = useGetAccountsQuery({ activeOnly: true });

  const [updateConfig, { isLoading: saving }] = useUpdateFinanceConfigMutation();

  const [formData, setFormData] = React.useState<UpdateFinanceConfigRequest>({
    defaultCashAccountId: undefined,
    defaultBankAccountId: undefined,
    defaultReceivableAccountId: undefined,
    defaultPayableAccountId: undefined,
    defaultSalesAccountId: undefined,
    defaultCogsAccountId: undefined,
    defaultInventoryAccountId: undefined,
    defaultVatOutputAccountId: undefined,
    defaultVatInputAccountId: undefined,
    defaultRetainedEarningsAccountId: undefined,
    defaultTdsPayableAccountId: undefined,
    defaultCustomerAdvanceAccountId: undefined,
    autoPostSalesInvoices: true,
    autoPostCustomerReceipts: true,
    autoPostSupplierPayments: true,
    autoPostPosSales: true,
    autoPostStockAdjustments: true,
    autoPostPurchaseInvoices: true,
  });

  // Load config into form
  React.useEffect(() => {
    if (config) {
      setFormData({
        defaultCashAccountId: config.defaultCashAccountId ?? undefined,
        defaultBankAccountId: config.defaultBankAccountId ?? undefined,
        defaultReceivableAccountId: config.defaultReceivableAccountId ?? undefined,
        defaultPayableAccountId: config.defaultPayableAccountId ?? undefined,
        defaultSalesAccountId: config.defaultSalesAccountId ?? undefined,
        defaultCogsAccountId: config.defaultCogsAccountId ?? undefined,
        defaultInventoryAccountId: config.defaultInventoryAccountId ?? undefined,
        defaultVatOutputAccountId: config.defaultVatOutputAccountId ?? undefined,
        defaultVatInputAccountId: config.defaultVatInputAccountId ?? undefined,
        defaultRetainedEarningsAccountId: config.defaultRetainedEarningsAccountId ?? undefined,
        defaultTdsPayableAccountId: config.defaultTdsPayableAccountId ?? undefined,
        defaultCustomerAdvanceAccountId: config.defaultCustomerAdvanceAccountId ?? undefined,
        autoPostSalesInvoices: config.autoPostSalesInvoices,
        autoPostCustomerReceipts: config.autoPostCustomerReceipts,
        autoPostSupplierPayments: config.autoPostSupplierPayments,
        autoPostPosSales: config.autoPostPosSales,
        autoPostStockAdjustments: config.autoPostStockAdjustments ?? true,
        autoPostPurchaseInvoices: config.autoPostPurchaseInvoices ?? true,
      });
    }
  }, [config]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await updateConfig(formData).unwrap();
      toast.success("लेखा सेटिङ सफलतापूर्वक सुरक्षित भयो (Finance configuration updated)");
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to update finance configuration"));
    }
  };

  const renderAccountSelect = (
    value: number | null | undefined,
    onChange: (val: number | undefined) => void,
    placeholder: string
  ) => (
    <Select
      value={value ? String(value) : "NONE"}
      onValueChange={(val) => onChange(val === "NONE" ? undefined : Number(val))}
    >
      <SelectTrigger className="h-9 text-xs sm:text-sm">
        <SelectValue placeholder={placeholder} />
      </SelectTrigger>
      <SelectContent className="max-h-60">
        <SelectItem value="NONE">छैन (Not Configured)</SelectItem>
        {accounts?.map((acc) => (
          <SelectItem key={acc.id} value={String(acc.id)}>
            <span className="font-mono text-[11px] text-muted-foreground mr-1.5">
              [{acc.code}]
            </span>
            {acc.name}
            {acc.nameNepali ? ` (${acc.nameNepali})` : ""}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  );

  return (
    <div className="space-y-6 max-w-4xl p-4 sm:p-6 pb-20">
      {/* Header */}
      <ListPageHeader
        title="लेखा सेटिङ (Finance Configuration)"
        description="Map default General Ledger accounts for automated double-entry postings from Sales, POS, Procurement, and Inventory modules."
      />

      <form onSubmit={handleSubmit} className="space-y-6">
        {/* Automated Double-Entry Posting Switches */}
        <Card className="shadow-sm border">
          <CardHeader className="p-4 sm:p-6 pb-3 sm:pb-4">
            <CardTitle className="text-sm sm:text-base flex items-center gap-2">
              <Zap className="h-4 w-4 sm:h-5 sm:w-5 text-amber-500" />
              स्वत: गोश्वारा भौचर प्रविष्टि (Automated GL Voucher Postings)
            </CardTitle>
            <CardDescription className="text-xs">
              When enabled, real-time events from operational modules trigger balanced double-entry vouchers automatically.
            </CardDescription>
          </CardHeader>
          <CardContent className="p-4 sm:p-6 pt-0 space-y-3">
            <div className="flex items-center justify-between p-3 sm:p-3.5 border rounded-lg bg-muted/20 gap-3">
              <div className="space-y-0.5">
                <Label className="text-xs sm:text-sm font-medium">बिक्री बिल प्रविष्टि (Sales Invoice Auto-Posting)</Label>
                <p className="text-[11px] sm:text-xs text-muted-foreground">
                  Dr. Accounts Receivable, Cr. Sales Revenue, Cr. Output VAT
                </p>
              </div>
              <Switch
                checked={formData.autoPostSalesInvoices}
                onCheckedChange={(checked) =>
                  setFormData((prev) => ({ ...prev, autoPostSalesInvoices: checked }))
                }
              />
            </div>

            <div className="flex items-center justify-between p-3 sm:p-3.5 border rounded-lg bg-muted/20 gap-3">
              <div className="space-y-0.5">
                <Label className="text-xs sm:text-sm font-medium">ग्राहक भुक्तानी रसिद (Customer Receipt Auto-Posting)</Label>
                <p className="text-[11px] sm:text-xs text-muted-foreground">
                  Dr. Cash / Bank Account, Cr. Accounts Receivable
                </p>
              </div>
              <Switch
                checked={formData.autoPostCustomerReceipts}
                onCheckedChange={(checked) =>
                  setFormData((prev) => ({ ...prev, autoPostCustomerReceipts: checked }))
                }
              />
            </div>

            <div className="flex items-center justify-between p-3 sm:p-3.5 border rounded-lg bg-muted/20 gap-3">
              <div className="space-y-0.5">
                <Label className="text-xs sm:text-sm font-medium">आपूर्तिकर्ता भुक्तानी (Supplier Payment Auto-Posting)</Label>
                <p className="text-[11px] sm:text-xs text-muted-foreground">
                  Dr. Accounts Payable, Cr. Cash / Bank Account
                </p>
              </div>
              <Switch
                checked={formData.autoPostSupplierPayments}
                onCheckedChange={(checked) =>
                  setFormData((prev) => ({ ...prev, autoPostSupplierPayments: checked }))
                }
              />
            </div>

            <div className="flex items-center justify-between p-3 sm:p-3.5 border rounded-lg bg-muted/20 gap-3">
              <div className="space-y-0.5">
                <Label className="text-xs sm:text-sm font-medium">पीओएस बिक्री (POS Checkout Auto-Posting)</Label>
                <p className="text-[11px] sm:text-xs text-muted-foreground">
                  Dr. Cash in Till / Bank POS, Cr. Sales Revenue, Cr. Output VAT
                </p>
              </div>
              <Switch
                checked={formData.autoPostPosSales}
                onCheckedChange={(checked) =>
                  setFormData((prev) => ({ ...prev, autoPostPosSales: checked }))
                }
              />
            </div>

            <div className="flex items-center justify-between p-3 sm:p-3.5 border rounded-lg bg-muted/20 gap-3">
              <div className="space-y-0.5">
                <Label className="text-xs sm:text-sm font-medium">भौतिक मौज्दात मिलान (Stock Adjustment Auto-Posting)</Label>
                <p className="text-[11px] sm:text-xs text-muted-foreground">
                  Shortage: Dr. Shrinkage Expense, Cr. Inventory; Overage: Dr. Inventory, Cr. Gain
                </p>
              </div>
              <Switch
                checked={formData.autoPostStockAdjustments}
                onCheckedChange={(checked) =>
                  setFormData((prev) => ({ ...prev, autoPostStockAdjustments: checked }))
                }
              />
            </div>

            <div className="flex items-center justify-between p-3 sm:p-3.5 border rounded-lg bg-muted/20 gap-3">
              <div className="space-y-0.5">
                <Label className="text-xs sm:text-sm font-medium">खरिद बिल तथा डेबिट नोट (Purchase Invoices & Returns)</Label>
                <p className="text-[11px] sm:text-xs text-muted-foreground">
                  Invoice: Dr. Inventory/Expense, Dr. Input VAT, Cr. AP, Cr. TDS; Return: Dr. AP, Cr. Inventory, Cr. VAT
                </p>
              </div>
              <Switch
                checked={formData.autoPostPurchaseInvoices}
                onCheckedChange={(checked) =>
                  setFormData((prev) => ({ ...prev, autoPostPurchaseInvoices: checked }))
                }
              />
            </div>
          </CardContent>
        </Card>

        {/* Banking & Cash Accounts Mapping */}
        <Card className="shadow-sm border">
          <CardHeader className="p-4 sm:p-6 pb-3 sm:pb-4">
            <CardTitle className="text-sm sm:text-base flex items-center gap-2">
              <Landmark className="h-4 w-4 sm:h-5 sm:w-5 text-emerald-600 dark:text-emerald-400" />
              नगद तथा बैंक पूर्वनिर्धारित खाताहरू (Cash & Bank Defaults)
            </CardTitle>
          </CardHeader>
          <CardContent className="p-4 sm:p-6 pt-0 grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div className="space-y-1.5">
              <Label className="text-xs font-semibold">मुख्य नगद खाता (Default Cash Account)</Label>
              {renderAccountSelect(
                formData.defaultCashAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultCashAccountId: val })),
                "नगद खाता छान्नुहोस्..."
              )}
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs font-semibold">मुख्य बैंक खाता (Default Bank Account)</Label>
              {renderAccountSelect(
                formData.defaultBankAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultBankAccountId: val })),
                "बैंक खाता छान्नुहोस्..."
              )}
            </div>
          </CardContent>
        </Card>

        {/* Sales & Procurement GL Mapping */}
        <Card className="shadow-sm border">
          <CardHeader className="p-4 sm:p-6 pb-3 sm:pb-4">
            <CardTitle className="text-sm sm:text-base flex items-center gap-2">
              <ShoppingCart className="h-4 w-4 sm:h-5 sm:w-5 text-blue-600 dark:text-blue-400" />
              बिक्री तथा खरिद खाता म्यापिङ (Sales & Procurement Mapping)
            </CardTitle>
          </CardHeader>
          <CardContent className="p-4 sm:p-6 pt-0 grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div className="space-y-1.5">
              <Label className="text-xs font-semibold">आसामी खाता (Accounts Receivable)</Label>
              {renderAccountSelect(
                formData.defaultReceivableAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultReceivableAccountId: val })),
                "आसामी खाता छान्नुहोस्..."
              )}
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs font-semibold">साहु खाता (Accounts Payable)</Label>
              {renderAccountSelect(
                formData.defaultPayableAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultPayableAccountId: val })),
                "साहु खाता छान्नुहोस्..."
              )}
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs font-semibold">बिक्री आम्दानी खाता (Sales Revenue Account)</Label>
              {renderAccountSelect(
                formData.defaultSalesAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultSalesAccountId: val })),
                "बिक्री आम्दानी खाता छान्नुहोस्..."
              )}
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs font-semibold">बिक्री भ्याट खाता (VAT Output 13%)</Label>
              {renderAccountSelect(
                formData.defaultVatOutputAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultVatOutputAccountId: val })),
                "बिक्री भ्याट खाता छान्नुहोस्..."
              )}
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs font-semibold">ग्राहक अग्रिम / अग्रिम आम्दानी दायित्व (Customer Advances / Unearned Revenue)</Label>
              {renderAccountSelect(
                formData.defaultCustomerAdvanceAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultCustomerAdvanceAccountId: val })),
                "ग्राहक अग्रिम दायित्व खाता छान्नुहोस्..."
              )}
              <p className="text-[11px] text-muted-foreground">Unallocated receipt advances are credited here instead of Accounts Receivable.</p>
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs font-semibold">खरिद भ्याट खाता (VAT Input 13%)</Label>
              {renderAccountSelect(
                formData.defaultVatInputAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultVatInputAccountId: val })),
                "खरिद भ्याट खाता छान्नुहोस्..."
              )}
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs font-semibold">संचित नाफा कोष (Retained Earnings Account)</Label>
              {renderAccountSelect(
                formData.defaultRetainedEarningsAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultRetainedEarningsAccountId: val })),
                "संचित नाफा खाता छान्नुहोस्..."
              )}
            </div>

            <div className="space-y-1.5 sm:col-span-2">
              <Label className="text-xs font-semibold">कट्टी कर दायित्व खाता (TDS Payable Account - A/C 2050)</Label>
              {renderAccountSelect(
                formData.defaultTdsPayableAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultTdsPayableAccountId: val })),
                "कट्टी कर खाता छान्नुहोस्..."
              )}
            </div>
          </CardContent>
        </Card>

        {/* Inventory & COGS GL Mapping */}
        <Card className="shadow-sm border">
          <CardHeader className="p-4 sm:p-6 pb-3 sm:pb-4">
            <CardTitle className="text-sm sm:text-base flex items-center gap-2">
              <Package className="h-4 w-4 sm:h-5 sm:w-5 text-purple-600 dark:text-purple-400" />
              मौज्दात तथा बिक्री लागत खाता (Inventory & COGS Mapping)
            </CardTitle>
          </CardHeader>
          <CardContent className="p-4 sm:p-6 pt-0 grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div className="space-y-1.5">
              <Label className="text-xs font-semibold">मौज्दात सम्पत्ति खाता (Inventory Asset)</Label>
              {renderAccountSelect(
                formData.defaultInventoryAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultInventoryAccountId: val })),
                "मौज्दात सम्पत्ति खाता छान्नुहोस्..."
              )}
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs font-semibold">बिक्री भएको वस्तुको लागत (COGS)</Label>
              {renderAccountSelect(
                formData.defaultCogsAccountId,
                (val) => setFormData((prev) => ({ ...prev, defaultCogsAccountId: val })),
                "लागत खाता छान्नुहोस्..."
              )}
            </div>
          </CardContent>
        </Card>

        {/* Save Button */}
        <div className="flex justify-end pt-2">
          <Button type="submit" disabled={saving} className="w-full sm:w-auto bg-primary hover:bg-primary/90 h-10 px-6">
            <Save className="mr-2 h-4 w-4" />
            {saving ? "सुरक्षित हुँदैछ..." : "सेटिङ सुरक्षित गर्नुहोस् (Save Configuration)"}
          </Button>
        </div>
      </form>
    </div>
  );
}
