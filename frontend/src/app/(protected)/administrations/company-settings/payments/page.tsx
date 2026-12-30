"use client";

import { useSearchParams } from "next/navigation";
import { readActiveFiscalSelection } from "@/services/business-context";
import { PaymentGatewaysManager } from "@/components/payments/payment-gateways-manager";

export default function CompanyPaymentGatewaysPage() {
  const searchParams = useSearchParams();
  const selection = readActiveFiscalSelection();
  const companyId = Number(searchParams.get("companyId")) || selection?.companyId || 0;
  const companyName = searchParams.get("companyName") || selection?.companyName || "Active Company";

  return <PaymentGatewaysManager companyId={companyId} companyName={companyName} />;
}
