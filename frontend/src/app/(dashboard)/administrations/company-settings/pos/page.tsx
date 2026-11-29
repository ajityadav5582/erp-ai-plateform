"use client";

import { useSearchParams } from "next/navigation";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetCompanyQuery } from "@/services/company.service";
import { useAppSelector } from "@/store/hooks";
import PosRestaurantSettingsTab from "@/components/companies/pos-restaurant-settings-tab";

export default function PosCompanyConfigPage() {
  const searchParams = useSearchParams();
  const queryCompanyId = Number(searchParams?.get("companyId")) || null;
  const selection = readActiveFiscalSelection();
  const companyId = queryCompanyId || selection?.companyId || 0;
  const { data: companyData } = useGetCompanyQuery(companyId, { skip: !companyId });
  const companyName = companyData?.companyName || selection?.companyName || "Active Company";
  const tenantId = useAppSelector((s) => s.auth.tenantId);
  const isRestaurant =
    companyData?.businessType === "RESTAURANT" ||
    companyData?.businessType === "CAFE" ||
    companyData?.businessType === "HOTEL";

  return (
    <div className="container mx-auto max-w-4xl p-4 sm:p-6 space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Point of Sale (POS) Settings</h1>
        <p className="text-muted-foreground text-sm">
          Configure payment channels, cashier defaults, cash rounding, and operational workflows for {companyName}.
        </p>
      </div>

      <PosRestaurantSettingsTab
        companyId={companyId}
        tenantId={tenantId}
        isRestaurantOrHospitality={isRestaurant}
      />
    </div>
  );
}
